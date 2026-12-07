package com.tudorEnterprises.bagofholding.navigation

import com.tudorEnterprises.bagofholding.ui.screens.gm.GmToolsScreen
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.constants.UserRole
import com.tudorEnterprises.bagofholding.ui.screens.CreateUserScreen
import com.tudorEnterprises.bagofholding.ui.screens.DMLandingScreen
import com.tudorEnterprises.bagofholding.ui.screens.DmOrPlayerScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetCampaignBaseScreen
import com.tudorEnterprises.bagofholding.ui.screens.CampaignJournalScreen
import com.tudorEnterprises.bagofholding.ui.screens.CampaignNpcsScreen
import com.tudorEnterprises.bagofholding.ui.screens.SessionRecapScreen
import com.tudorEnterprises.bagofholding.ui.screens.LiveSessionDmScreen
import com.tudorEnterprises.bagofholding.ui.screens.LiveSessionPlayerScreen
import com.tudorEnterprises.bagofholding.ui.screens.PlayerCombatScreen
import com.tudorEnterprises.bagofholding.ui.screens.DiceScreen
import com.tudorEnterprises.bagofholding.ui.screens.PreparedEncountersScreen
import com.tudorEnterprises.bagofholding.ui.screens.CharacterSheetScreen
import com.tudorEnterprises.bagofholding.ui.screens.LoginScreen
import com.tudorEnterprises.bagofholding.ui.screens.PlayerLandingScreen
import com.tudorEnterprises.bagofholding.ui.screens.SettingsScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetCampaignInventoryScreen
import com.tudorEnterprises.bagofholding.ui.screens.GetInventoryItemScreen
import com.tudorEnterprises.bagofholding.ui.screens.wizard.CharacterWizardScreen


@Composable
fun NavigationController() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Home.route, // Starts at Login
    ) {
        composable(route = Screen.Home.route) {
            LoginScreen(navController = navController)
        }
        composable(route = Screen.CreateUser.route) {
            CreateUserScreen(navController = navController)
        }
        composable(route = Screen.DmOrPlayer.route) {
            DmOrPlayerScreen(navController = navController)
        }
        composable(route = Screen.DMLanding.route) {
            DMLandingScreen(navController = navController)
        }
        composable(route = Screen.PlayerLanding.route) {
            PlayerLandingScreen(navController = navController)
        }
        composable(route = Screen.Settings.route) {
            SettingsScreen(navController = navController)
        }
        composable(route = Screen.CharacterWizard.route) {
            CharacterWizardScreen(navController = navController)
        }
        composable(route = Screen.Campaign.route + "/{campaignId}",
            arguments = listOf(navArgument("campaignId") { type = NavType.IntType })) {
            backStackEntry ->
            val campaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0
            GetCampaignBaseScreen(navController = navController, campaignId = campaignId)
        }
        composable(route = Screen.LiveSessionDm.route + "/{campaignId}",
            arguments = listOf(navArgument("campaignId") { type = NavType.IntType })) { backStackEntry ->
            LiveSessionDmScreen(navController = navController, campaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0)
        }
        composable(route = Screen.LiveSessionPlayer.route + "/{campaignId}/{characterId}",
            arguments = listOf(
                navArgument("campaignId") { type = NavType.IntType },
                navArgument("characterId") { type = NavType.IntType }
            )) { backStackEntry ->
            LiveSessionPlayerScreen(
                navController = navController,
                campaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0,
                characterId = backStackEntry.arguments?.getInt("characterId") ?: 0
            )
        }
        composable(route = Screen.PlayerCombat.route + "/{campaignId}/{characterId}",
            arguments = listOf(
                navArgument("campaignId") { type = NavType.IntType },
                navArgument("characterId") { type = NavType.IntType }
            )) { backStackEntry ->
            PlayerCombatScreen(
                navController = navController,
                campaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0,
                characterId = backStackEntry.arguments?.getInt("characterId") ?: 0
            )
        }
        composable(route = Screen.Dice.route + "/{characterId}?name={name}",
            arguments = listOf(
                navArgument("characterId") { type = NavType.IntType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )) { backStackEntry ->
            DiceScreen(
                navController = navController,
                characterId = backStackEntry.arguments?.getInt("characterId") ?: 0,
                characterName = backStackEntry.arguments?.getString("name") ?: ""
            )
        }
        composable(route = Screen.PreparedEncounters.route + "/{campaignId}?name={name}",
            arguments = listOf(
                navArgument("campaignId") { type = NavType.IntType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )) { backStackEntry ->
            PreparedEncountersScreen(
                navController = navController,
                campaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0,
                campaignName = backStackEntry.arguments?.getString("name") ?: ""
            )
        }
        composable(route = Screen.GmTools.route + "?tab={tab}&campaignId={campaignId}&live={live}",
            arguments = listOf(
                navArgument("tab") { type = NavType.StringType; defaultValue = "items" },
                navArgument("campaignId") { type = NavType.IntType; defaultValue = 0 },
                navArgument("live") { type = NavType.BoolType; defaultValue = false }
            )) { backStackEntry ->
            GmToolsScreen(
                navController = navController,
                initialTab = backStackEntry.arguments?.getString("tab") ?: "items",
                defaultCampaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0,
                fromLiveSession = backStackEntry.arguments?.getBoolean("live") ?: false,
            )
        }
        composable(route = Screen.CampaignNpcs.route + "/{campaignId}?name={name}",
            arguments = listOf(
                navArgument("campaignId") { type = NavType.IntType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )) { backStackEntry ->
            CampaignNpcsScreen(
                navController = navController,
                campaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0,
                campaignName = backStackEntry.arguments?.getString("name") ?: ""
            )
        }
        composable(route = Screen.SessionRecap.route + "/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.IntType })) { backStackEntry ->
            SessionRecapScreen(
                navController = navController,
                sessionId = backStackEntry.arguments?.getInt("sessionId") ?: 0,
            )
        }
        composable(route = Screen.CampaignJournal.route + "/{campaignId}?name={name}",
            arguments = listOf(
                navArgument("campaignId") { type = NavType.IntType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )) { backStackEntry ->
            CampaignJournalScreen(
                navController = navController,
                campaignId = backStackEntry.arguments?.getInt("campaignId") ?: 0,
                campaignName = backStackEntry.arguments?.getString("name") ?: ""
            )
        }
        composable(route = Screen.LevelUp.route + "/{characterId}?name={name}",
            arguments = listOf(
                navArgument("characterId") { type = NavType.IntType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )) { backStackEntry ->
            com.tudorEnterprises.bagofholding.ui.screens.LevelUpScreen(
                navController = navController,
                characterId = backStackEntry.arguments?.getInt("characterId") ?: 0,
                characterName = backStackEntry.arguments?.getString("name") ?: "",
            )
        }
        composable(route = Screen.CharacterSheet.route + "/{characterId}/{canEdit}?name={name}",
            arguments = listOf(
                navArgument("characterId") { type = NavType.IntType },
                navArgument("canEdit") { type = NavType.BoolType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )) { backStackEntry ->
            CharacterSheetScreen(
                navController = navController,
                characterId = backStackEntry.arguments?.getInt("characterId") ?: 0,
                characterName = backStackEntry.arguments?.getString("name") ?: "",
                canEdit = backStackEntry.arguments?.getBoolean("canEdit") ?: false
            )
        }
        composable(
            route = Screen.CampaignInventory.route + "/{id}/{name}/{userRole}?playerCampaignId={playerCampaignId}",
            arguments = listOf(
                navArgument("id") { type = NavType.IntType },
                navArgument("name") { type = NavType.StringType },
                navArgument("userRole") { type = NavType.StringType },
                navArgument("playerCampaignId") { type = NavType.StringType; nullable = true; defaultValue = null } // Optional argument for player campaigns
            )
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getInt("id") ?: 0
            val name = backStackEntry.arguments?.getString("name") ?: ""
            val userRole = backStackEntry.arguments?.getString("userRole") ?: UserRole.PLAYER.role

            val playerCampaignIdString = backStackEntry.arguments?.getString("playerCampaignId")
            val playerCampaignId = playerCampaignIdString?.toIntOrNull()

            GetCampaignInventoryScreen(
                navController = navController,
                id = id,
                name = name,
                userRole = userRole,
                playerCampaignId = playerCampaignId
            )
        }
        composable(route = Screen.InventoryItem.route + "/{itemId}/{userRole}?campaignId={campaignId}&characterId={characterId}",
            arguments = listOf(
                navArgument("itemId") { type = NavType.IntType },
                navArgument("userRole") { type = NavType.StringType },
                navArgument("campaignId") { type = NavType.StringType; nullable = true; defaultValue = null }, // Optional argument for campaign ID
                navArgument("characterId") { type = NavType.StringType; nullable = true; defaultValue = null } // Optional argument for character ID
            )
        ) { backStackEntry ->
            val itemId = backStackEntry.arguments?.getInt("itemId") ?: 0
            val userRole = backStackEntry.arguments?.getString("userRole") ?: UserRole.PLAYER.role

            val campaignIdString = backStackEntry.arguments?.getString("campaignId")
            val campaignId = campaignIdString?.toIntOrNull()
            val characterIdString = backStackEntry.arguments?.getString("characterId")
            val characterId = characterIdString?.toIntOrNull()

            GetInventoryItemScreen(
                navController = navController,
                inventoryItemId = itemId,
                userRole = userRole,
                campaignId = campaignId,
                characterId = characterId
            )
        }

    }
}