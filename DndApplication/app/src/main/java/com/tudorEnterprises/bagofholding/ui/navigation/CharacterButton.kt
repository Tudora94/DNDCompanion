package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.ui.components.ListRowCard
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/** A character in the player's list: tap to open, with its campaign underneath and a delete button. */
@Composable
fun GetCharacterButtons(characterName: CharacterNameData, onDelete: () -> Unit, navController: NavController) {
    ListRowCard(
        title = characterName.characterName,
        subtitle = characterName.campaignName?.takeIf { it.isNotBlank() } ?: "Not in a campaign yet",
        onClick = { navController.navigate(Screen.Character.route + "/${characterName.syncCharacterId}") },
        onDelete = onDelete,
        deleteDescription = "Delete ${characterName.characterName}",
    )
}

@Preview
@Composable
private fun GetCharacterButtonsPreview() {
    DndApplicationTheme {
        GetCharacterButtons(CharacterNameData("Mira Ashgrove", 1, campaignName = "The Sunken Crown"), { }, rememberNavController())
    }
}
