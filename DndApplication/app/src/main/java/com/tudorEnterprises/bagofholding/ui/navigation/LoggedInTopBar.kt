package com.tudorEnterprises.bagofholding.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.R
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.objects.DeviceData
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun GetAppBarTopLoggedIn(navController: NavController) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val currentScreen by navController.currentBackStackEntryAsState()

    DndApplicationTheme {
        CenterAlignedTopAppBar(
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.primary,
                titleContentColor = MaterialTheme.colorScheme.inversePrimary,
            ),
            navigationIcon = {
                if (currentScreen?.destination?.route != Screen.DmOrPlayer.route) {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            tint = MaterialTheme.colorScheme.inversePrimary,
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "back"
                        )
                    }
                }
            },
            title = {
                Text(
                    text = context.getString(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge
                )
            },
            actions = {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(imageVector = Icons.Default.Menu, contentDescription = "Menu",
                        tint = MaterialTheme.colorScheme.inversePrimary)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        onClick = {
                            menuExpanded = false
                            if (currentScreen?.destination?.route != Screen.Settings.route) {
                                navController.navigate(Screen.Settings.route)
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Logout") },
                        onClick = {
                            menuExpanded = false
                            // Remove the tokens and every cached campaign, character, item and journal entry,
                            // so the next person to sign in on this phone starts clean (#160).
                            DeviceData.clearAll(context)
                            // Clear the back stack so Back can't return to signed-in screens.
                            navController.navigate(Screen.Home.route) {
                                popUpTo(navController.graph.id) { inclusive = true }
                            }
                        }
                    )
                }
            }
        )
    }
}

@Preview
@Composable
private fun GetScreen() {
    val navController = rememberNavController()
    GetAppBarTopLoggedIn(navController)
}