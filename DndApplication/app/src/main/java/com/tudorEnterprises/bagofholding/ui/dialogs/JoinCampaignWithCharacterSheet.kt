package com.tudorEnterprises.bagofholding.ui.dialogs

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.ui.components.AppChip
import com.tudorEnterprises.bagofholding.ui.components.AppTextField
import com.tudorEnterprises.bagofholding.ui.components.FormSheet
import com.tudorEnterprises.bagofholding.ui.components.MutedText

/** Join a campaign from the Characters list: the room code, and which character to bring. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JoinCampaignWithCharacterSheet(
    characters: List<CharacterNameData>,
    onDismiss: () -> Unit,
    onConfirm: (roomCode: String, character: CharacterNameData) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var chosenId by remember { mutableStateOf(characters.singleOrNull()?.syncCharacterId) }
    val chosen = characters.firstOrNull { it.syncCharacterId == chosenId }

    FormSheet(
        title = "Join a campaign",
        onDismiss = onDismiss,
        confirmText = "Join",
        onConfirm = { chosen?.let { onConfirm(code.trim(), it) } },
        confirmEnabled = code.isNotBlank() && chosen != null,
    ) {
        AppTextField(value = code, onValueChange = { code = it }, label = "Room code", labelAbove = true)
        MutedText("Which character are you bringing?")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            characters.forEach { c ->
                AppChip(label = c.characterName, selected = c.syncCharacterId == chosenId, onClick = { chosenId = c.syncCharacterId })
            }
        }
    }
}
