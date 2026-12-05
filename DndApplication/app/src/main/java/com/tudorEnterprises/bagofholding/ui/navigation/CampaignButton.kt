package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.foundation.layout.Arrangement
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
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignNameData
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.InitialDot
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.Tag
import com.tudorEnterprises.bagofholding.ui.components.TagStyle
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle

/** A campaign on the Campaigns list: name, a Live tag while a session runs, the player count and their initials. */
@Composable
fun GetCampaignButtons(
    campaignName: CampaignNameData,
    onDelete: () -> Unit,
    navController: NavController,
    partyNames: List<String> = emptyList(),
    live: Boolean = false,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { navController.navigate(Screen.Campaign.route + "/${campaignName.syncCampaignId}") },
        role = Role.Button,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        campaignName.campaignName,
                        style = HeadingStyle.copy(fontSize = 18.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (live) Tag("Live", TagStyle.Live, Modifier.padding(start = 8.dp))
                }
                MutedText(
                    when (partyNames.size) {
                        0 -> "No players yet"
                        1 -> "1 player"
                        else -> "${partyNames.size} players"
                    },
                    Modifier.padding(top = 2.dp),
                )
                if (partyNames.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 8.dp)) {
                        partyNames.take(6).forEach { InitialDot(it) }
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete ${campaignName.campaignName}", tint = AppColors.Muted)
            }
        }
    }
}

@Preview
@Composable
private fun GetCampaignButtonsPreview() {
    DndApplicationTheme {
        GetCampaignButtons(CampaignNameData("The Sunken Crown"), { }, rememberNavController(), listOf("Mira", "Bram", "Tess"), live = true)
    }
}
