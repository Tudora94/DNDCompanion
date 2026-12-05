package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.objects.PlayerContext
import androidx.compose.runtime.LaunchedEffect
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.ui.components.SettingsButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.constants.Buttons
import com.tudorEnterprises.bagofholding.ui.components.NavCard
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

@Composable
fun DmOrPlayerScreen(navController: NavController) {
    // Leaving a character behind: the player nav belongs to the character that was open.
    LaunchedEffect(Unit) { PlayerContext.clear() }

    DndApplicationTheme {
        Scaffold { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenHeader("Who's playing?", "You can switch any time from Settings.", actions = { SettingsButton(onClick = { navController.navigate(Screen.Settings.route) }) })
                NavCard(
                    title = Buttons.Player.buttonText,
                    description = "Your characters, their sheets and items, and joining a live session.",
                    icon = Icons.Filled.Person,
                    onClick = { navController.navigate(Buttons.Player.buttonRoute.route) },
                )
                NavCard(
                    title = Buttons.DungeonMaster.buttonText,
                    description = "Run campaigns: items and secrets, the journal, prep and live sessions.",
                    icon = Icons.Filled.Star,
                    onClick = { navController.navigate(Buttons.DungeonMaster.buttonRoute.route) },
                )
            }
        }
    }
}

@Preview
@Composable
private fun GetScreen() {
    val navController = rememberNavController()
    DmOrPlayerScreen(navController)
}
