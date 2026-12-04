package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.dataStorage.tables.CampaignNameData
import com.tudorEnterprises.bagofholding.ui.components.ListRowCard
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

/** A campaign in the GM's list: tap to open, with a delete button. */
@Composable
fun GetCampaignButtons(campaignName: CampaignNameData, onDelete: () -> Unit, navController: NavController) {
    ListRowCard(
        title = campaignName.campaignName,
        onClick = { navController.navigate(Screen.Campaign.route + "/${campaignName.syncCampaignId}") },
        onDelete = onDelete,
        deleteDescription = "Delete ${campaignName.campaignName}",
    )
}

@Preview
@Composable
private fun GetCampaignButtonsPreview() {
    DndApplicationTheme {
        GetCampaignButtons(CampaignNameData("The Sunken Crown"), { }, rememberNavController())
    }
}
