package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.dataStorage.tables.CharacterNameData
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.InitialTile
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle

/**
 * A character on the Characters list: initial tile, name, level and class (when the sheet has them), and the
 * campaign in blue, or "No campaign yet".
 */
@Composable
fun GetCharacterButtons(
    characterName: CharacterNameData,
    onDelete: () -> Unit,
    navController: NavController,
    level: Int? = null,
    className: String? = null,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { navController.navigate(Screen.Character.route + "/${characterName.syncCharacterId}") },
        role = Role.Button,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InitialTile(characterName.characterName)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(
                    characterName.characterName,
                    style = HeadingStyle.copy(fontSize = 18.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val summary = listOfNotNull(
                    level?.takeIf { it > 0 }?.let { "Lvl $it" },
                    className?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (summary.isNotBlank()) MutedText(summary, Modifier.padding(top = 2.dp))
                val campaign = characterName.campaignName?.takeIf { it.isNotBlank() }
                Text(
                    campaign ?: "No campaign yet",
                    color = if (campaign != null) AppColors.InfoText else AppColors.Dim,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete ${characterName.characterName}", tint = AppColors.Muted)
            }
        }
    }
}

@Preview
@Composable
private fun GetCharacterButtonsPreview() {
    DndApplicationTheme {
        GetCharacterButtons(CharacterNameData("Mira Ashgrove", 1, campaignName = "The Sunken Crown"), { }, rememberNavController(), 3, "Bard")
    }
}
