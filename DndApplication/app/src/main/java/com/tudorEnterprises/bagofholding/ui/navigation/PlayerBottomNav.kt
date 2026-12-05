package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.campaignJournalRoute
import com.tudorEnterprises.bagofholding.constants.characterSheetRoute
import com.tudorEnterprises.bagofholding.constants.liveSessionPlayerRoute
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import com.tudorEnterprises.bagofholding.objects.PlayerTab
import com.tudorEnterprises.bagofholding.objects.playerTabsFor
import com.tudorEnterprises.bagofholding.ui.theme.AppColors

/**
 * The player's bottom nav: Sheet, Table (the live session) and Journal for the character they opened.
 * Shows nothing when the screen isn't about that character or their campaign. Pass the character or the
 * campaign this screen is about.
 */
@Composable
fun PlayerBottomNav(
    navController: NavController,
    selected: PlayerTab,
    characterId: Int? = null,
    campaignId: Int? = null,
) {
    val seat = PlayerContext.seat
    val tabs = playerTabsFor(seat, characterId, campaignId)
    if (seat == null || tabs.isEmpty()) return
    val seatCampaignId = seat.campaignId ?: return

    NavigationBar(containerColor = AppColors.Card, contentColor = AppColors.Text) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = {
                    if (tab == selected) return@NavigationBarItem
                    val route = when (tab) {
                        PlayerTab.Sheet -> characterSheetRoute(seat.characterId, seat.characterName, canEdit = true)
                        PlayerTab.Table -> liveSessionPlayerRoute(seatCampaignId, seat.characterId)
                        PlayerTab.Journal -> campaignJournalRoute(seatCampaignId, seat.campaignName.orEmpty())
                    }
                    navController.navigate(route) {
                        // Tabs replace each other above the character screen, so Back goes to the character.
                        popUpTo(Screen.Character.route + "/{characterId}")
                        launchSingleTop = true
                    }
                },
                icon = {
                    Icon(
                        when (tab) {
                            PlayerTab.Sheet -> Icons.Filled.Person
                            PlayerTab.Table -> Icons.Filled.PlayArrow
                            PlayerTab.Journal -> Icons.Filled.DateRange
                        },
                        contentDescription = null,
                    )
                },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = AppColors.OnGold,
                    selectedTextColor = AppColors.Gold,
                    indicatorColor = AppColors.Gold,
                    unselectedIconColor = AppColors.Muted,
                    unselectedTextColor = AppColors.Muted,
                ),
            )
        }
    }
}
