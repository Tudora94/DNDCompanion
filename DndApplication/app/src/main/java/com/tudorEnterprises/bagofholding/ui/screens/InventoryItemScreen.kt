package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import com.tudorEnterprises.bagofholding.ui.dialogs.ItemFormSheet
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.ui.components.HeaderIconButton
import com.tudorEnterprises.bagofholding.objects.InventoryItem
import com.tudorEnterprises.bagofholding.dataStorage.tables.details
import com.tudorEnterprises.bagofholding.dataModels.ItemDetails
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Edit
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.constants.ItemType
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.dataModels.responses.ItemSectionResponse
import com.tudorEnterprises.bagofholding.dataStorage.CampaignCharacterSqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.InventorySqlActivity
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignCharactersData
import com.tudorEnterprises.bagofholding.dataStorage.tables.InventoryItemData
import com.tudorEnterprises.bagofholding.dataStorage.tables.sections
import com.tudorEnterprises.bagofholding.networking.InventoryHttp
import com.tudorEnterprises.bagofholding.services.GenericRefreshService
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.components.appFieldColors
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        var showEdit by remember { mutableStateOf(false) }
        var showGiveAway by remember { mutableStateOf(false) }
        var confirmDelete by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        val isDm = userRole == UserRole.DUNGEON_MASTER.role
        val scope = rememberCoroutineScope()
        val http = remember { InventoryHttp(context) }
        // The party: the GM's holder names and delete warning, and who a player can give the item to.
        val party by characterSql.getPlayersForCampaign(campaignId ?: 0).collectAsStateWithLifecycle(initialValue = emptyList())

        /** Runs an item change with a fresh update time, shows any error, then re-fetches the item. */
        fun itemAction(action: suspend (updateTime: Long) -> String?) {
            if (busy) return
            busy = true
            scope.launch {
                val lastUpdate = inventorySql.getItemUpdateTime(inventoryItemId) ?: 0L
                val error = action(maxOf(Instant.now().epochSecond, lastUpdate + 1))
                if (error != null) Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                refreshItem(context, inventorySql, userRole, campaignId, characterId)
                busy = false
            }
        }

        if (!isDm && campaignId != null) {
            // Players need the party for "Give away"; the GM's list is kept fresh by the inventory screen.
            LaunchedEffect(campaignId) { GenericRefreshService(context).fetchAndUpdateCampaignCharacters(characterSql, campaignId) }
        }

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


        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxWidth()
                    .fillMaxHeight(),
            ) {
                ScreenHeader(
                    title = inventory?.itemName.orEmpty().ifBlank { "Item" },
                    subtitle = ItemType.fromValue(inventory?.itemType ?: 0).label,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onBack = { navController.navigateUp() },
                    actions = {
                        if (isDm && inventory != null && inventory?.itemId != 0) {
                            HeaderIconButton(Icons.Default.Edit, "Edit item", onClick = { showEdit = true })
                        }
                    },
                )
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
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = getCurrentCharacterName(characterId, selectedOption,  charactersWithDefault) ?: "None",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Assigned to") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                                },
                                colors = appFieldColors(),
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )

                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false },
                                containerColor = AppColors.CardRaised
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
                        ) { Text("Give a copy to everyone in the campaign", color = AppColors.Gold) }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val details = inventory?.details() ?: ItemDetails()
                    item { ItemStatsCard(details) }
                    if (isDm) {
                        item {
                            NameRevealCard(inventory?.itemName.orEmpty(), details) { reveal ->
                                itemAction { t -> http.setNameRevealed(inventoryItemId, reveal, t) }
                            }
                        }
                    }
                    item {
                        // The holder uses charges; the GM can use one for them at the table, and refill.
                        val holds = !isDm && inventory?.characterId != null
                        ChargesCard(
                            details = details,
                            busy = busy,
                            onUse = if (isDm || holds) ({ itemAction { t -> if (http.useCharge(inventoryItemId, t) != null) null else "No charges left" } }) else null,
                            onRefill = if (isDm) ({ itemAction { t -> if (http.refillCharges(inventoryItemId, t) != null) null else "Couldn't refill the charges" } }) else null,
                        )
                    }
                    if (!inventory?.description.isNullOrBlank()) {
                        item {
                            AppCard(Modifier.fillMaxWidth()) {
                                SectionHeader("Description")
                                BodyText(inventory?.description.orEmpty())
                            }
                        }
                    }
                    if (!inventory?.detail.isNullOrBlank()) {
                        item {
                            AppCard(Modifier.fillMaxWidth()) {
                                SectionHeader("Rules")
                                Text(parseStyledText(inventory?.detail.orEmpty()), color = AppColors.Text, fontSize = 15.sp)
                            }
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
                    if (isDm && inventory != null && inventory?.itemId != 0) {
                        item {
                            TextButton(onClick = { showAddSectionDialog = true }) {
                                Text("+ Add secret section", color = AppColors.Gold)
                            }
                        }
                        item {
                            TextButton(onClick = { confirmDelete = true }) {
                                Text("Delete item", color = AppColors.DangerText)
                            }
                        }
                    }
                    if (!isDm && inventory?.characterId != null && campaignId != null) {
                        item {
                            SecondaryButton("Give away", onClick = { showGiveAway = true }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

            }
        }

        val current = inventory
        if (showEdit && current != null) {
            ItemFormSheet(
                initial = InventoryItem(
                    name = current.itemName,
                    description = current.description.orEmpty(),
                    detail = current.detail.orEmpty(),
                    itemType = ItemType.fromValue(current.itemType),
                    details = current.details(),
                ),
                onDismiss = { showEdit = false },
                onConfirm = { edited, _ ->
                    showEdit = false
                    itemAction { t -> http.updateItem(inventoryItemId, edited, t) }
                },
            )
        }

        if (showGiveAway && current != null) {
            GiveAwaySheet(
                itemName = current.itemName,
                targets = giveAwayTargets(party, characterId),
                onDismiss = { showGiveAway = false },
                onGive = { target ->
                    showGiveAway = false
                    val toId = target.playerId ?: return@GiveAwaySheet
                    scope.launch {
                        val lastUpdate = inventorySql.getItemUpdateTime(inventoryItemId) ?: 0L
                        val error = http.giveItemToCharacter(inventoryItemId, toId, maxOf(Instant.now().epochSecond, lastUpdate + 1))
                        if (error == null) {
                            Toast.makeText(context, "${target.characterName ?: "They"} now has ${current.itemName}", Toast.LENGTH_SHORT).show()
                            inventorySql.deleteItemById(inventoryItemId)
                            navController.navigateUp()
                        } else {
                            Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }

        if (confirmDelete && current != null) {
            val holder = party.firstOrNull { it.playerId == current.characterId }?.characterName
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Delete ${current.itemName}?") },
                text = { Text(deleteItemWarning(holder, current.characterId != null)) },
                confirmButton = {
                    Button(onClick = {
                        confirmDelete = false
                        scope.launch {
                            if (http.deleteItem(inventoryItemId)) {
                                inventorySql.deleteItemById(inventoryItemId)
                                navController.navigateUp()
                            } else {
                                Toast.makeText(context, "Couldn't delete the item", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it") } },
            )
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
    // The GM sees hidden sections with a muted border; revealed ones get the gold "selected" border.
    AppCard(modifier = Modifier.fillMaxWidth(), selected = isDm && section.isRevealed) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = section.title.uppercase(),
                style = HeadingStyle.copy(fontSize = 15.sp),
                modifier = Modifier.weight(1f)
            )
            if (isDm) {
                Text(
                    text = if (section.isRevealed) "Revealed" else "Hidden",
                    fontSize = 13.sp,
                    color = if (section.isRevealed) AppColors.Gold else AppColors.Muted
                )
                Switch(
                    checked = section.isRevealed,
                    onCheckedChange = onRevealChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AppColors.OnGold,
                        checkedTrackColor = AppColors.Gold,
                        uncheckedThumbColor = AppColors.Muted,
                        uncheckedTrackColor = AppColors.Background,
                        uncheckedBorderColor = AppColors.Outline
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                IconButton(onClick = onDelete) {
                    Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete section", tint = AppColors.Muted)
                }
            }
        }
        Text(
            text = parseStyledText(section.body),
            color = AppColors.Text,
            fontSize = 15.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun AddSectionDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    FormSheet(
        title = "New secret section",
        onDismiss = onDismiss,
        confirmText = "Add",
        onConfirm = { onConfirm(title, body) },
        confirmEnabled = title.isNotBlank(),
    ) {
        MutedText("Players won't see this until you reveal it.")
        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= 255) title = it },
            label = { Text("Title (e.g. Curse)") },
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            label = { Text("What it reveals") },
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

    }
}

private val previewSections = listOf(
    ItemSectionResponse(1, 1, 0, "Effect", "+1 to <b>Wisdom</b> saving throws while worn.", isRevealed = true),
    ItemSectionResponse(2, 1, 1, "Curse", "Once attuned, you can't remove it until the curse is broken.", isRevealed = false)
)

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Sections - GM view")
@Composable
internal fun ItemSectionsDmPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            previewSections.forEach { ItemSectionCard(it, isDm = true, onRevealChange = {}, onDelete = {}) }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1220, name = "Sections - player view")
@Composable
internal fun ItemSectionsPlayerPreview() {
    DndApplicationTheme {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            previewSections.filter { it.isRevealed }.forEach { ItemSectionCard(it, isDm = false, onRevealChange = {}, onDelete = {}) }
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