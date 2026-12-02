package com.tudorEnterprises.bagofholding.ui.screens

import android.content.Context
import android.util.Log
import androidx.compose.runtime.rememberCoroutineScope
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataModels.responses.ItemSectionResponse
import com.tudorEnterprises.bagofholding.dataStorage.tables.sections
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.InventorySqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.ui.navigation.GetAppBarTopLoggedIn
import com.tudorEnterprises.bagofholding.ui.navigation.GetBottomAppBar
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GetInventoryItemScreen(
    inventoryItemId: Int,
    campaignId: Int? = null, // Default to null if not provided, i.e. when a player accesses the screen
//    inventoryName: String,
//    inventoryItemDescription: String,
//    inventoryItemDetail: String,
    userRole: String,
    navController: NavController,
    characterId: Int? = null //this is used when the item is assigned to a character, otherwise it will be null
) {
    val context = LocalContext.current
    val characterSql = CampaignCharacterSqlActivity(context)
    val inventorySql = InventorySqlActivity(context) //to get inventory items for the campaign

    DndApplicationTheme {

        var expanded by remember { mutableStateOf(false) }
        var selectedOption by remember { mutableStateOf(-1) }
        var showAddSectionDialog by remember { mutableStateOf(false) }
        val isDm = userRole == UserRole.DUNGEON_MASTER.role

        // Keep the item fresh so a section the DM reveals appears on the player's screen mid-session.
        LaunchedEffect(inventoryItemId) {
            while (true) {
                refreshItem(context, inventorySql, userRole, campaignId, characterId)
                delay(5000)
            }
        }

        val inventory by inventorySql.getInventoryItemById(inventoryItemId)
            .collectAsStateWithLifecycle(initialValue = InventoryItemData(
                itemId = 0,
                itemName = "",
                description = "",
                detail = "",
                characterId = null,
                campaignId = campaignId ?: 0,
                updateTime = 0
            ))


        Scaffold(
            topBar = { GetAppBarTopLoggedIn(navController) },
            bottomBar = { GetBottomAppBar() }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxWidth()
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
//                Column(
//                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
//                    horizontalAlignment = Alignment.Start
//                ) {
//                    Text(
//                        text = "Inventory Item",
//                        style = MaterialTheme.typography.labelLarge,
//                        modifier = Modifier.padding(top = 8.dp)
//                    )
//                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                ) {
                    Text(
                        text = ItemType.fromValue(inventory?.itemType ?: 0).label,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
                if (userRole == UserRole.DUNGEON_MASTER.role) //will only display if the user is a DM
                {
                    // Fetch the list of characters for the campaign
                    val characters by characterSql.getPlayersForCampaign(campaignId ?: 0)
                        .collectAsStateWithLifecycle(initialValue = emptyList())


                    val charactersWithDefault = listOf(
                        CampaignCharactersData(
                            playerId = null, // -1 is used as a default value for "None" in the dropdown
                            characterName = "None",
                            id = -1,
                            userId = "System",
                            campaignId = campaignId
                        )
                    ) + characters

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Assigned to:",
                            maxLines = 1,
                            modifier = Modifier
                                .weight(5f),
                            style = MaterialTheme.typography.headlineMedium,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.weight(1f))

                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded },
                            modifier = Modifier.weight(6f)
                        ) {
                            TextField(
                                value = getCurrentCharacterName(characterId, selectedOption,  charactersWithDefault) ?: "None",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Select player") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                                },
                                modifier = Modifier.menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                charactersWithDefault.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.characterName ?: "None") },
                                        onClick = {
                                            selectedOption = option.playerId ?: 0 // -1 is used as a default value for "None" in the dropdown
                                            expanded = false
                                            onItemSelected(
                                                option.playerId,
                                                inventoryItemId,
                                                campaignId ?: 0,
                                                context,
                                                inventorySql
                                            )
                                        }
                                    )
                                }
                            }

                        }
                    }
                    // Handouts often go to the whole party: each character gets their own copy, secret sections included.
                    if (inventory?.characterId == null && inventory?.itemId != 0 && campaignId != null) {
                        val giveScope = rememberCoroutineScope()
                        TextButton(
                            onClick = {
                                giveScope.launch {
                                    val error = InventoryHttp(context).giveItemToCampaign(inventoryItemId, campaignId)
                                    Toast.makeText(context, error ?: "Everyone in the campaign has their own copy", Toast.LENGTH_SHORT).show()
                                    if (error == null) refreshItem(context, inventorySql, userRole, campaignId, characterId)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) { Text("Give a copy to everyone in the campaign") }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = "Item Name",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                            )

                            Text(
                                text = inventory?.itemName ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = "Item Description",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                            )

                            Text(
                                text = inventory?.description ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = "Item Details",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                            )

                            Text(
                                text = parseStyledText(inventory?.detail?:""),     //inventory?.detail?.replace("\\n", "\n") ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                    val sections = inventory?.sections() ?: emptyList()
                    items(sections, key = { it.id }) { section ->
                        ItemSectionCard(
                            section = section,
                            isDm = isDm,
                            onRevealChange = { revealed ->
                                runSectionAction(context, inventorySql, inventoryItemId, userRole, campaignId, characterId) { updateTime ->
                                    InventoryHttp(context).setSectionRevealed(section.id, revealed, updateTime)
                                }
                            },
                            onDelete = {
                                runSectionAction(context, inventorySql, inventoryItemId, userRole, campaignId, characterId) { updateTime ->
                                    InventoryHttp(context).deleteSection(section.id, updateTime)
                                }
                            }
                        )
                    }
                    val hiddenCount = inventory?.hiddenSectionCount ?: 0
                    if (!isDm && hiddenCount > 0) {
                        item {
                            HiddenSectionsCard(hiddenCount)
                        }
                    }
                    if (isDm && inventory != null && inventory?.itemId != 0) {
                        item {
                            TextButton(
                                onClick = { showAddSectionDialog = true },
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text("+ Add secret section")
                            }
                        }
                    }
                }

            }
        }

        if (showAddSectionDialog) {
            AddSectionDialog(
                onDismiss = { showAddSectionDialog = false },
                onConfirm = { title, body ->
                    showAddSectionDialog = false
                    runSectionAction(context, inventorySql, inventoryItemId, userRole, campaignId, characterId) { updateTime ->
                        InventoryHttp(context).addSection(inventoryItemId, title, body, updateTime)
                    }
                }
            )
        }

    }
}

@Composable
internal fun ItemSectionCard(
    section: ItemSectionResponse,
    isDm: Boolean,
    onRevealChange: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f)
                )
                if (isDm) {
                    Text(
                        text = if (section.isRevealed) "Revealed" else "Hidden",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(
                        checked = section.isRevealed,
                        onCheckedChange = onRevealChange,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    IconButton(onClick = onDelete) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete section")
                    }
                }
            }
            Text(
                text = parseStyledText(section.body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
internal fun HiddenSectionsCard(hiddenCount: Int) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = "???", style = MaterialTheme.typography.labelLarge)
            Text(
                text = if (hiddenCount == 1) "There's more to this item still to discover."
                else "There are $hiddenCount more things about this item still to discover.",
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun AddSectionDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New secret section") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Players won't see this until you reveal it.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 255) title = it },
                    label = { Text("Title (e.g. Curse)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("What it reveals") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            ElevatedButton(
                onClick = { onConfirm(title, body) },
                enabled = title.isNotBlank() || body.isNotBlank()
            ) { Text("Add") }
        },
        dismissButton = { ElevatedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private val previewSections = listOf(
    ItemSectionResponse(1, 1, 0, "Effect", "+1 to <b>Wisdom</b> saving throws while worn.", isRevealed = true),
    ItemSectionResponse(2, 1, 1, "Curse", "Once attuned, you can't remove it until the curse is broken.", isRevealed = false)
)

@Preview(showBackground = true, name = "Sections - DM view")
@Composable
internal fun ItemSectionsDmPreview() {
    DndApplicationTheme {
        Column {
            previewSections.forEach { ItemSectionCard(it, isDm = true, onRevealChange = {}, onDelete = {}) }
        }
    }
}

@Preview(showBackground = true, name = "Sections - player view")
@Composable
internal fun ItemSectionsPlayerPreview() {
    DndApplicationTheme {
        Column {
            previewSections.filter { it.isRevealed }.forEach { ItemSectionCard(it, isDm = false, onRevealChange = {}, onDelete = {}) }
            HiddenSectionsCard(hiddenCount = 1)
        }
    }
}

private suspend fun refreshItem(
    context: Context,
    sql: InventorySqlActivity,
    userRole: String,
    campaignId: Int?,
    characterId: Int?
) {
    try {
        if (userRole == UserRole.DUNGEON_MASTER.role) {
            if (campaignId != null) {
                GenericRefreshService(context).fetchAndUpdateInventoryItems(sql, campaignId, userRole)
            }
        } else if (characterId != null && campaignId != null) {
            GenericRefreshService(context).fetchAndUpdateInventoryItems(sql, characterId, userRole, campaignId)
        }
    } catch (exception: Exception) {
        Log.e("InventoryItemScreen", "Error refreshing item: ${exception.message}")
    }
}

/**
 * Sends a section change to the server, then re-fetches so the screen shows the result.
 * The update time is kept strictly increasing: the sync skips items whose update time hasn't changed,
 * so two changes within the same second would otherwise leave the screen stale.
 */
private fun runSectionAction(
    context: Context,
    sql: InventorySqlActivity,
    itemId: Int,
    userRole: String,
    campaignId: Int?,
    characterId: Int?,
    action: suspend (updateTime: Long) -> Boolean
) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val lastUpdate = sql.getItemUpdateTime(itemId) ?: 0L
            val updateTime = maxOf(Instant.now().epochSecond, lastUpdate + 1)
            if (action(updateTime)) {
                refreshItem(context, sql, userRole, campaignId, characterId)
            } else {
                Log.e("InventoryItemScreen", "Section change was rejected for item $itemId")
            }
        } catch (exception: Exception) {
            Log.e("InventoryItemScreen", "Error changing section: ${exception.message}")
        }
    }
}

private fun onItemSelected(
    playerId: Int?,
    itemId: Int,
    campaignId: Int,
    context: Context,
    sql: InventorySqlActivity
) {
    // Handle the selection of the item
    // This function can be used to update the state or perform an action based on the selected item
    Log.d(
        "InventoryItemScreen",
        "Selected character ID: $playerId for item ID: $itemId, campaign ID: $campaignId"
    )

    CoroutineScope(Dispatchers.IO).launch {
        val updateTime = Instant.now().epochSecond

        try {
            val success = InventoryHttp(context).assignItemToPlayer(
                itemId = itemId,
                playerId = playerId,
                campaignId = campaignId,
                updateTime = updateTime
            )


        if (success) {
            //update playerId in sql
            sql.assignItemToPlayer(
                itemId = itemId,
                campaignId = campaignId,
                characterId = playerId,
                updateTime = updateTime
            )
        }
        } catch (exception: Exception) {
            Log.e("InventoryItemScreen", "Error assigning item to player: ${exception.message}")
        }
    }
}

private fun getCurrentCharacterName(
    characterId: Int?,
    selectedOption: Int,
    characters: List<CampaignCharactersData>
) : String? {
    Log.d("GetCurrentCharacterName", "characterId: $characterId, selectedOption: $selectedOption, characters size: ${characters.size}")
    if((characterId == null && selectedOption == -1) || characterId == -1)  // -1 is used as a default value for "None" in the dropdown
    {
        return null
    }
    if( selectedOption != -1) {
        return characters.find { it.playerId == selectedOption }?.characterName ?: "None"

    }
    return characters.find { it.playerId == characterId }?.characterName ?: "None"
}

fun parseStyledText(input: String): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var index = 0

    while (index < input.length) {
        when {
            input.startsWith("<b>", index) -> {
                val end = input.indexOf("</b>", index)
                if (end != -1) {
                    val boldText = input.substring(index + 3, end)
                    builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(boldText)
                    }
                    index = end + 4
                } else {
                    builder.append("<b>")
                    index += 3
                }
            }

            input.startsWith("<i>", index) -> {
                val end = input.indexOf("</i>", index)
                if (end != -1) {
                    val italicText = input.substring(index + 3, end)
                    builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(italicText)
                    }
                    index = end + 4
                } else {
                    builder.append("<i>")
                    index += 3
                }
            }

            input.startsWith("\\n", index) -> {
                builder.append("\n")
                index += 2
            }

            else -> {
                builder.append(input[index])
                index++
            }
        }
    }

    return builder.toAnnotatedString()
}