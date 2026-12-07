package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.tudorEnterprises.bagofholding.AppMetadata
import com.tudorEnterprises.bagofholding.ui.components.SecondaryButton
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.networking.AccountHttp
import com.tudorEnterprises.bagofholding.objects.DeviceData
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.ui.components.BodyText
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.components.SectionHeader
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme
import kotlinx.coroutines.launch

/** The CC-BY-4.0 attribution the SRD 5.2.1 licence requires (see docs/srd-plan.md). */
const val SRD_ATTRIBUTION =
    "This work includes material from the System Reference Document 5.2.1 (\"SRD 5.2.1\") by Wizards of the Coast LLC, " +
        "available at https://www.dndbeyond.com/srd. The SRD 5.2.1 is licensed under the Creative Commons Attribution 4.0 " +
        "International License, available at https://creativecommons.org/licenses/by/4.0/legalcode."

/** The fonts' licences ask for their copyright notices; the full licences ship in the app under assets/licenses. */
const val FONT_ATTRIBUTION =
    "Headings use the Cinzel font, Copyright 2020 The Cinzel Project Authors. Text uses the Inter font, " +
        "Copyright 2020 The Inter Project Authors. Both are licensed under the SIL Open Font License 1.1."

@Composable
fun SettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showConfirm by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var deleted by remember { mutableStateOf(false) }

    fun deleteAccount() {
        deleting = true
        error = null
        scope.launch {
            val failure = AccountHttp(context).deleteAccount()
            deleting = false
            if (failure == null) {
                DeviceData.clearAll(context)
                showConfirm = false
                deleted = true
            } else {
                error = failure
            }
        }
    }

    fun goToLogin() {
        navController.navigate(Screen.Home.route) {
            // Clear the whole back stack so Back can't return to signed-in screens.
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }

    DndApplicationTheme {
        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenHeader("Settings", onBack = { navController.navigateUp() })

                SectionHeader("Account")
                AppCard {
                    SecondaryButton(
                        "Switch between player and GM",
                        onClick = {
                            navController.navigate(Screen.DmOrPlayer.route) {
                                popUpTo(Screen.DmOrPlayer.route) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryButton(
                        "Log out",
                        onClick = {
                            // Remove the tokens and every cached campaign, character, item and journal entry,
                            // so the next person to sign in on this phone starts clean (#160).
                            DeviceData.clearAll(context)
                            goToLogin()
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                AppCard {
                    BodyText("Deleting your account permanently removes it and all of your data.")
                    Button(
                        onClick = { error = null; showConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Text("Delete account")
                    }
                }

                SectionHeader("About")
                AppCard {
                    BodyText("Bag of Holding, version ${AppMetadata.versionName}")
                    BodyText("Character creation is compatible with fifth edition, using the SRD 5.2.1 rules.", Modifier.padding(top = 8.dp))
                    MutedText(SRD_ATTRIBUTION, Modifier.padding(top = 8.dp))
                    MutedText(FONT_ATTRIBUTION, Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        if (showConfirm) {
            AlertDialog(
                onDismissRequest = { if (!deleting) showConfirm = false },
                title = { Text("Delete your account?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "This permanently deletes your account, your characters and journal entries, " +
                                "and any campaigns you run along with their items, sessions and journals. " +
                                "This can't be undone."
                        )
                        if (deleting) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(32.dp)
                                    .align(Alignment.CenterHorizontally)
                            )
                        }
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { deleteAccount() },
                        enabled = !deleting,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text("Yes, delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConfirm = false }, enabled = !deleting) {
                        Text("Cancel")
                    }
                },
            )
        }

        if (deleted) {
            AlertDialog(
                onDismissRequest = { goToLogin() },
                title = { Text("Account deleted") },
                text = { Text("Your account and data have been deleted, and you've been logged out.") },
                confirmButton = {
                    TextButton(onClick = { goToLogin() }) { Text("OK") }
                },
            )
        }
    }
}

@Preview
@Composable
private fun GetScreen() {
    val navController = rememberNavController()
    SettingsScreen(navController)
}
