package com.tudorEnterprises.bagofholding.ui.screens

import com.tudorEnterprises.bagofholding.ui.components.ScreenInsets
import com.tudorEnterprises.bagofholding.ui.theme.HeadingStyle
import com.tudorEnterprises.bagofholding.ui.theme.AppColors
import com.tudorEnterprises.bagofholding.ui.components.MutedText
import com.tudorEnterprises.bagofholding.ui.components.AppCard
import com.tudorEnterprises.bagofholding.objects.SecureStorage
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import com.tudorEnterprises.bagofholding.objects.PlayerContext
import androidx.compose.runtime.LaunchedEffect
import com.tudorEnterprises.bagofholding.constants.Screen
import com.tudorEnterprises.bagofholding.ui.components.SettingsButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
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
import com.tudorEnterprises.bagofholding.ui.components.ScreenHeader
import com.tudorEnterprises.bagofholding.ui.theme.DndApplicationTheme

@Composable
fun DmOrPlayerScreen(navController: NavController) {
    // Leaving a character behind: the player nav belongs to the character that was open.
    LaunchedEffect(Unit) { PlayerContext.clear() }

    val context = LocalContext.current
    val username = remember { SecureStorage.getUsername(context)?.takeIf { it.isNotBlank() } }

    DndApplicationTheme {
        Scaffold(contentWindowInsets = ScreenInsets) { innerPadding ->
            // The two role cards sit in the middle of the space under the header (#218). heightIn keeps that space
            // at least the screen's height, so the column still scrolls on short screens or with large text.
            BoxWithConstraints(Modifier.padding(innerPadding).fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(horizontal = 16.dp),
                ) {
                    ScreenHeader(
                        title = username?.let { "Welcome back, $it" } ?: "Welcome back",
                        subtitle = "Who sits at the table tonight?",
                        actions = { SettingsButton(onClick = { navController.navigate(Screen.Settings.route) }) },
                    )
                    Spacer(Modifier.weight(1f))
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        RoleCard(
                            title = Buttons.Player.buttonText,
                            description = "Your characters, their sheets and items, and joining a live session.",
                            icon = Icons.Filled.Person,
                            onClick = { navController.navigate(Buttons.Player.buttonRoute.route) },
                        )
                        RoleCard(
                            title = Buttons.DungeonMaster.buttonText,
                            description = "Run campaigns: items and secrets, the journal, prep and live sessions.",
                            icon = Icons.Filled.Star,
                            onClick = { navController.navigate(Buttons.DungeonMaster.buttonRoute.route) },
                        )
                        MutedText(
                            "You can switch roles any time from Settings.",
                            Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    // The header's height again, so the cards are centred on the screen rather than below the header.
                    Spacer(Modifier.height(72.dp))
                }
            }
        }
    }
}

/** A large card for choosing to play or to run the game. */
@Composable
private fun RoleCard(title: String, description: String, icon: ImageVector, onClick: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, role = Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(AppColors.GoldDim),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = AppColors.GoldLight, modifier = Modifier.size(32.dp))
            }
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(title, style = HeadingStyle.copy(fontSize = 22.sp, color = AppColors.Gold))
                MutedText(description, Modifier.padding(top = 4.dp))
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
